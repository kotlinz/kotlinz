def check_checkout_credentials(steps)
  steps.each do |step|
    next unless step['uses']&.match?(/\Aactions\/checkout@/i)
    next if step.dig('with', 'persist-credentials') == false

    abort 'Checkout steps must set persist-credentials: false.'
  end
end
